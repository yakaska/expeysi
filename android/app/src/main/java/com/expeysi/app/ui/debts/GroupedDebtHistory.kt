package com.expeysi.app.ui.debts

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.LocalizedDates
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtDueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtLoanEntry
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtLoanGroup
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtUnallocatedResidual
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtKindLabelRes
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** Высота простой скруглённой полосы прогресса карточки. */
private val ProgressHeight = 6.dp

/** Тач-цель хвостового шеврона раскрытия 48dp: глиф без собственного действия. */
private val ChevronTarget = 48.dp

/** Глиф шеврона внутри тач-цели. */
private val ChevronIconSize = 24.dp

/** Размер круглой тональной плашки стрелки направления. */
private val DirectionBadgeSize = 28.dp

/** Размер стрелки направления внутри тональной плашки. */
private val DirectionIconSize = 20.dp

/** Втяжка главного столбца шапки, прогресса и записей: плашка, зазор. */
private val HeaderTitleIndent = DirectionBadgeSize + DebtStyle.gap

/** Виды записей, отменяемые из шторки: денежные погашения, не списания. */
private val repaymentKinds: Set<DebtOpKind> = setOf(
    DebtOpKind.REPAY_IN,
    DebtOpKind.REPAY_OUT,
)

/** Префикс ключа состояния шторки деталей: запись внутри карточки. */
private const val SheetEntryPrefix = "entry:"

/** Префикс ключа состояния шторки деталей: сам долг. */
private const val SheetLoanPrefix = "loan:"

/**
 * История контрагента ровными тональными карточками долгов без рамки,
 * выровненными по существующему экранному отступу: одна карточка на выдачу или
 * заём. Карточки сгруппированы только по статусу, без залипающих дней и
 * стик-шапок: три единых шапки без подложки с количеством — «Активные (N)»,
 * «Нераспределённые (N)», «Закрытые (N)» — flush с краем карточек по
 * экранному отступу 16dp. Активная секция по умолчанию открыта, закрытая —
 * свёрнута; активных нет — подпись «Нет активных долгов», а самая свежая
 * закрытая карточка раскрыта по умолчанию; выбор секции и раскрытие карточки
 * переживают поворот и навигацию ([rememberSaveable]). Отметок «погашено»
 * карточки не носят: закрытие видно секцией и приглушением без альфы
 * поверх текста.
 *
 * Шапка карточки: ведущая тональная круглая плашка со стрелкой направления
 * (выдача — вверх, заём — вниз) в цвете стороны долга, название и
 * подзаголовок — компактная дата ([debtCompactDateTime]: время у
 * сегодняшней, короткая дата в текущем году, с годом в предыдущем;
 * просрочка — приглушёнными метаданными без красного), в хвосте — номинал
 * и 48dp-шеврон раскрытия без собственного действия. Цвет ведёт позицию
 * долга: выдача — зелёная «должны мне», заём — красная «должен я»; им же
 * окрашен номинал. Прогресс и суммы — только у активного долга, уже
 * получившего погашение: полоса первичным цветом и один нейтральный
 * «осталось»; нулевой оплате блока нет («погашено 0» не печатается).
 * Названия, иконки и суммы записей нейтральны; у закрытого долга цветных
 * мест нет — сама карточка приглушена без альфы поверх текста.
 *
 * Вся карточка — цель раскрытия: тап разворачивает и сворачивает вложенные
 * записи с анимацией размера, состояние раскрытия озвучено; тапу больше
 * ничего не достаётся — правки на карте нет. Правка долга — долгим
 * нажатием: оно открывает шторку деталей самой карточки с нейтральным
 * действием «Править».
 *
 * Свайп влево остаётся ровно одним переходом на форму погашения
 * ([DebtSwipeBox], включая возврат при отмене) и живёт на карточке целиком
 * у активного долга с ненулевым остатком; у остальных карточек
 * горизонтальные жесты съедаются тач-слоопом ([horizontalDragGuard]).
 *
 * Вложенные записи раскрытой зоны — компактные строки «время, короткая
 * подпись, сумма» ([debtClockTime]) без долей и предупреждений: у записи
 * только время — полную дату со временем печатает шторка, а подписи строк
 * переносятся, не усекаются. Тап по строке открывает
 * модальную шторку деталей записи — там полная дата со временем, сумма,
 * доля платежа в этот долг (только когда платёж делится между разными
 * долгами: у целиком ушедшего в этот долг платежа доля совпадает с суммой
 * выше и не дублируется) и ровно два нейтральных действия: «Править» и,
 * у денежного погашения, «Отменить погашение». Отмена идёт по существующему
 * маршруту правки записи с одноразовым флагом: подтверждение удаления
 * открыто сразу, делившийся между долгами платёж назван в нём целиком
 * ([CounterpartyDebtHistory.repaymentCovers] живёт в подтверждении).
 * Строчных предупреждений и кнопок на карте больше нет.
 *
 * Порядок списка: шапка «Активные (N)» и открытые карточки, а при пустой
 * секции — подпись «Нет активных долгов»; затем шапка «Нераспределённые (N)»
 * и строки без доли ни в одном долге ([DebtLoanGroups.unmatched]) обычными
 * строками [renderRow], а рядом с ними — отдельные тональные карточки
 * излишков ([DebtLoanGroups.residuals], [UnallocatedDebtCard]): каждая
 * печатает свой точный излишек ровно один раз, подпись «Нет активных
 * долгов» их не прячет; затем шапка «Закрытые (N)» и, при раскрытии,
 * закрытые карточки: каждая несёт компактную дату на себе.
 *
 * Договор: вызывающий передаёт отфильтрованные строки ([DebtHistoryRow];
 * фильтр по валюте безопасен, а фильтры, рвущие пары «контрагент × валюта»,
 * исказят доли), словарь символов валют [currencySymbols] — тот же, что
 * печатает остальная история экрана, [actionsEnabled] — false, пока показан
 * снекбар отмены, и все пять переходов: правка транзакции, правка
 * корректировки, целевое погашение, одноразовый заход на отмену
 * погашения и [onApplyClick] — применение излишка выбранному долгу
 * парой «запись излишка → выбранный долг». [renderRow] рисует только
 * строки вне карточек. FIFO-логика
 * долей и остатков — целиком [CounterpartyDebtHistory.groupLoans], здесь
 * она не пересчитывается. Композиция — ребёнок, заполняющий высоту
 * (weight-Box или последний ребёнок Column). Вертикальный скролл здесь:
 * LazyColumn с нижним отступом, который передаёт вызывающий.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupedDebtHistory(
    rows: List<DebtHistoryRow>,
    currencySymbols: Map<String, String>,
    incomeColor: Color,
    expenseColor: Color,
    actionsEnabled: Boolean,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
    onCancelRepaymentClick: (String) -> Unit,
    onApplyClick: (repaymentId: String, loanId: String) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    bottomPadding: Dp = 72.dp,
    renderRow: @Composable (DebtHistoryRow) -> Unit,
) {
    val groups = remember(rows) { CounterpartyDebtHistory.groupLoans(rows) }
    // Аккордеон: состояние раскрытия — id карточки, переживает поворот и
    // смерть процесса. [touchedExpansion] отличает первый показ (раскрыта
    // первая активная) от явного свёртывания пользователем, а
    // [expandedFromSettled] — раскрытие уже закрытого долга: осевшая в
    // закрытые карточка раскрытой не остаётся, сам выбор пользователя — остаётся.
    var touchedExpansion by rememberSaveable { mutableStateOf(false) }
    var expandedLoanId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedFromSettled by rememberSaveable { mutableStateOf(false) }
    // Закрытая секция: до первого касания открыта, только когда активных
    // долгов нет; выбор пользователя — свёрнут или раскрыт — запоминается
    // и переживает поворот и навигацию.
    var settledTouched by rememberSaveable { mutableStateOf(false) }
    var settledExpanded by rememberSaveable { mutableStateOf(false) }
    // Шторка деталей: ключ «запись/долг + id» переживает поворот, а целевой
    // объект разрешается из групп в композиции; исчезнувшая запись молча
    // закрывает шторку, пустой шторки не бывает.
    var sheetTargetKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Шторка применения излишка к долгу: id записи погашения или списания,
    // чей излишек применяем; сама запись разрешается из групп в композиции.
    var applyTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    // Показ закрытой секции: без касаний — открыта при пустых активных,
    // после касаний — ровно выбор пользователя.
    val settledExpandedShown = if (settledTouched) settledExpanded else groups.open.isEmpty()
    // Раскрытая по умолчанию — первая активная карточка, а когда активных
    // нет — самая свежая закрытая; после первого касания — ровно выбор
    // пользователя, а карточка, переехавшая в закрытые, раскрытой не остаётся.
    val expandedId: String? = when {
        !touchedExpansion -> groups.open.firstOrNull()?.loan?.op?.id
            ?: groups.settled.firstOrNull()?.loan?.op?.id
        else -> expandedLoanId?.takeIf { id ->
            expandedFromSettled || groups.open.any { it.loan.op.id == id }
        }
    }
    val toggleLoan: (String, Boolean, Boolean) -> Unit = { id, isExpanded, fromSettled ->
        touchedExpansion = true
        if (isExpanded) {
            expandedLoanId = null
            expandedFromSettled = false
        } else {
            expandedLoanId = id
            expandedFromSettled = fromSettled
        }
    }
    // Нейтральная подпись долгого нажатия карточки: правка долга.
    val editActionLabel = stringResource(R.string.common_edit)
    val sheetTarget = remember(sheetTargetKey) { sheetTargetKey?.let(DebtSheetTarget::decode) }
    val sheetEntry = remember(groups, sheetTarget) {
        (sheetTarget as? DebtSheetTarget.Entry)?.let { target ->
            (groups.open.asSequence() + groups.settled.asSequence())
                .flatMap { group -> group.entries.asSequence() }
                .firstOrNull { entry -> entry.row.op.id == target.opId }
        }
    }
    val sheetLoan = remember(groups, sheetTarget) {
        (sheetTarget as? DebtSheetTarget.Loan)?.let { target ->
            (groups.open + groups.settled).firstOrNull { group -> group.loan.op.id == target.loanId }
        }
    }
    // Излишек шторки применения: разрешается из свежих групп в композиции;
    // исчезнувший излишек молча закрывает шторку — так же, как запись деталей.
    val applyRepaymentId = applyTargetId
    val applyResidual = remember(groups, applyRepaymentId) {
        groups.residuals.firstOrNull { it.row.op.id == applyRepaymentId }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DebtStyle.inset,
                top = 8.dp,
                end = DebtStyle.inset,
                bottom = bottomPadding,
            ),
            // Край карточек — существующий экранный отступ: без добавки.
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            // Статусные секции, дни не выделяются: единые шапки без
            // подложки, flush с краем карточек по экранному отступу 16dp.
            item(key = "debts-status-active") {
                DebtSectionHeader(labelRes = R.string.debts_status_active, count = groups.open.size)
            }
            if (groups.open.isEmpty()) {
                item(key = "debts-status-empty-active") {
                    Text(
                        text = stringResource(R.string.debts_status_no_active),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(
                    items = groups.open,
                    key = { "debts-card-open-${it.loan.op.id}" },
                ) { group ->
                    DebtLoanCard(
                        group = group,
                        expanded = expandedId == group.loan.op.id,
                        incomeColor = incomeColor,
                        expenseColor = expenseColor,
                        currencySymbols = currencySymbols,
                        editActionLabel = editActionLabel,
                        onToggleExpand = { toggleLoan(group.loan.op.id, expandedId == group.loan.op.id, false) },
                        onOpenLoanSheet = { sheetTargetKey = SheetLoanPrefix + group.loan.op.id },
                        onOpenEntrySheet = { id -> sheetTargetKey = SheetEntryPrefix + id },
                        onRepayClick = onRepayClick,
                    )
                }
            }
            // Записи без доли ни в одном долге и излишки записей с долями:
            // одна секция с количеством. Строки остаются видимыми строками
            // [renderRow], рядом — отдельные тональные карточки излишков
            // с точной суммой каждой; их излишек показывается ровно один
            // раз. Пустая активная секция карточек излишков не прячет:
            // одни лишь нераспределённые — секция не пустая.
            if (groups.unmatched.isNotEmpty() || groups.residuals.isNotEmpty()) {
                item(key = "debts-status-unallocated") {
                    DebtSectionHeader(
                        labelRes = R.string.debts_status_unallocated,
                        count = groups.unmatched.size + groups.residuals.size,
                    )
                }
                items(
                    items = groups.unmatched,
                    key = { "debts-row-unallocated-${it.op.id}" },
                ) { row ->
                    renderRow(row)
                }
                items(
                    items = groups.residuals,
                    key = { "debts-card-residual-${it.row.op.id}" },
                ) { residual ->
                    UnallocatedDebtCard(
                        residual = residual,
                        currencySymbols = currencySymbols,
                        applyEnabled = actionsEnabled,
                        onApplyClick = { applyTargetId = residual.row.op.id },
                        onOpenEntryClick = { sheetTargetKey = SheetEntryPrefix + residual.row.op.id },
                    )
                }
            }
            // Закрытые долги: без касаний открыты, только когда активных
            // нет; дата печатается на самой карточке.
            if (groups.settled.isNotEmpty()) {
                item(key = "debts-status-closed") {
                    DebtSectionHeader(
                        labelRes = R.string.debts_status_closed,
                        count = groups.settled.size,
                        expanded = settledExpandedShown,
                        onToggle = {
                            settledTouched = true
                            settledExpanded = !settledExpandedShown
                        },
                    )
                }
                if (settledExpandedShown) {
                    items(
                        items = groups.settled,
                        key = { "debts-card-settled-${it.loan.op.id}" },
                    ) { group ->
                        DebtLoanCard(
                            group = group,
                            expanded = expandedId == group.loan.op.id,
                            incomeColor = incomeColor,
                            expenseColor = expenseColor,
                            currencySymbols = currencySymbols,
                            editActionLabel = editActionLabel,
                            onToggleExpand = { toggleLoan(group.loan.op.id, expandedId == group.loan.op.id, true) },
                            onOpenLoanSheet = { sheetTargetKey = SheetLoanPrefix + group.loan.op.id },
                            onOpenEntrySheet = { id -> sheetTargetKey = SheetEntryPrefix + id },
                            onRepayClick = onRepayClick,
                        )
                    }
                }
            }
        }
        // Шторка деталей записи или долга: ровно одна, поверх списка.
        if (sheetEntry != null) {
            DebtDetailsSheet(onDismissRequest = { sheetTargetKey = null }) {
                DebtEntrySheetBody(
                    entry = sheetEntry,
                    currencySymbols = currencySymbols,
                    actionsEnabled = actionsEnabled,
                    onEditClick = {
                        val op = sheetEntry.row.op
                        sheetTargetKey = null
                        if (op.isAdjustment) onAdjustmentClick(op.id) else onOperationClick(op.id)
                    },
                    onCancelRepaymentClick = {
                        sheetTargetKey = null
                        onCancelRepaymentClick(sheetEntry.row.op.id)
                    },
                )
            }
        } else if (sheetLoan != null) {
            DebtDetailsSheet(onDismissRequest = { sheetTargetKey = null }) {
                DebtLoanSheetBody(
                    group = sheetLoan,
                    currencySymbols = currencySymbols,
                    incomeColor = incomeColor,
                    expenseColor = expenseColor,
                    onEditClick = {
                        sheetTargetKey = null
                        onOperationClick(sheetLoan.loan.op.id)
                    },
                )
            }
        } else if (applyResidual != null) {
            // Шторка применения излишка: выбор подходящего долга затем
            // подтверждение; без подходящих долгов — объяснение и правка.
            ApplyToDebtSheet(
                residual = applyResidual,
                rows = rows,
                currencySymbols = currencySymbols,
                applyEnabled = actionsEnabled,
                onDismissRequest = { applyTargetId = null },
                onConfirm = { repaymentId, loanId ->
                    applyTargetId = null
                    onApplyClick(repaymentId, loanId)
                },
                onEditClick = {
                    applyTargetId = null
                    val op = applyResidual.row.op
                    if (op.isAdjustment) onAdjustmentClick(op.id) else onOperationClick(op.id)
                },
            )
        }
    }
}

/**
 * Цель шторки деталей: запись внутри карточки долга или сам долг.
 * Ключ состояния — строка с префиксом; после поворота объект разрешается
 * заново из свежих групп.
 */
private sealed interface DebtSheetTarget {

    /** Запись внутри карточки: погашение или списание. */
    data class Entry(val opId: String) : DebtSheetTarget

    /** Сам долг: выдача или заём. */
    data class Loan(val loanId: String) : DebtSheetTarget

    companion object {

        /** Разбор ключа состояния: префикс решает, запись это или долг. */
        fun decode(key: String): DebtSheetTarget? = when {
            key.startsWith(SheetEntryPrefix) -> Entry(key.removePrefix(SheetEntryPrefix))
            key.startsWith(SheetLoanPrefix) -> Loan(key.removePrefix(SheetLoanPrefix))
            else -> null
        }
    }
}

/**
 * Карточка одного долга с решением о свайпе: активному долгу с ненулевым
 * остатком swipe-контейнер оборачивает всю карточку, свёрнутую и раскрытую
 * зоны целиком; закрытой остаётся только тап и долгое нажатие — свайпить
 * нечего, а длинные горизонтальные жесты не должны раскрывать карточку
 * по отпусканию пальца.
 */
@Composable
private fun DebtLoanCard(
    group: DebtLoanGroup,
    expanded: Boolean,
    incomeColor: Color,
    expenseColor: Color,
    currencySymbols: Map<String, String>,
    editActionLabel: String,
    onToggleExpand: () -> Unit,
    onOpenLoanSheet: () -> Unit,
    onOpenEntrySheet: (String) -> Unit,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
) {
    val loan = group.loan
    // Гасится только активный долг: свайп выдачи — «Принять возврат»,
    // свайп займа — «Погасить»; переход целевой — префил её остатка и цели.
    val swiped = !group.isSettled && group.outstandingMinor > 0L
    val receive = loan.op.kind == DebtOpKind.LEND
    val repayActionLabel = if (swiped) {
        stringResource(
            if (receive) R.string.debts_detail_action_receive else R.string.debts_action_repay,
        )
    } else {
        null
    }
    val onSwipeRepay: (() -> Unit)? = if (swiped) {
        {
            onRepayClick(
                if (receive) DebtDirection.IN else DebtDirection.OUT,
                loan.op.currencyCode,
                group.outstandingMinor,
                loan.op.id,
            )
        }
    } else {
        null
    }
    val cardContent: @Composable () -> Unit = {
        DebtLoanCardContent(
            group = group,
            expanded = expanded,
            repayActionLabel = repayActionLabel,
            editActionLabel = editActionLabel,
            incomeColor = incomeColor,
            expenseColor = expenseColor,
            currencySymbols = currencySymbols,
            onToggleExpand = onToggleExpand,
            onOpenLoanSheet = onOpenLoanSheet,
            onOpenEntrySheet = onOpenEntrySheet,
            onSwipeRepay = onSwipeRepay,
        )
    }
    if (onSwipeRepay != null) {
        DebtSwipeBox(
            onSwipeAction = onSwipeRepay,
            receive = receive,
            modifier = Modifier.fillMaxWidth(),
        ) {
            cardContent()
        }
    } else {
        // Свайпа нет: тач-слоопом съедаем горизонтальные жесты, тап, долгое
        // нажатие и вертикальный скролл списка не задеты.
        Box(modifier = Modifier.fillMaxWidth().horizontalDragGuard()) {
            cardContent()
        }
    }
}

/**
 * Тело карточки одного долга: ровная тональная карточка 16dp без рамки,
 * прижатая к существующему экранному отступу. Шапка в две строки — ведущая
 * тональная круглая плашка со стрелкой направления в цвете стороны долга,
 * название с подзаголовком-компактной датой ([debtCompactDateTime]) и,
 * в хвосте, номинал и 48dp-шеврон раскрытия без собственного действия.
 * Номинал в цвете позиции долга: выдача — зелёная «должны мне», заём —
 * красная «должен я», у закрытого долга — onSurfaceVariant, как и название.
 * Названия, подписи, иконки и суммы записей нейтральны. Прогресс — только у
 * активного долга, уже получившего погашение: полоса первичным цветом и
 * одним нейтральным «осталось» в tnum; нулевой оплате блока нет. Закрытая
 * карточка читается на приглушённой поверхности самого низкого тона без
 * альфы поверх текста: все цвета текста — явные роли схемы с контрастом
 * не ниже 4.5:1. Раскрытая зона —
 * подпись закрытия от срока и компактные строки записей; кнопок и
 * предупреждений на карте нет: правки и доли платежа живут в шторке деталей.
 * Тап по карточке разворачивает и сворачивает, долгое нажатие открывает
 * шторку деталей долга (правка долга); состояние раскрытия и равнозначное
 * погашение свайпом озвучены.
 */
@Composable
private fun DebtLoanCardContent(
    group: DebtLoanGroup,
    expanded: Boolean,
    repayActionLabel: String?,
    editActionLabel: String,
    incomeColor: Color,
    expenseColor: Color,
    currencySymbols: Map<String, String>,
    onToggleExpand: () -> Unit,
    onOpenLoanSheet: () -> Unit,
    onOpenEntrySheet: (String) -> Unit,
    onSwipeRepay: (() -> Unit)?,
) {
    val loan = group.loan
    val currency = debtCurrencyMarker(loan.op.currencyCode, currencySymbols)
    // Цвет позиции долга: выданный — должны мне, взятый — должен я.
    // Тон несут тональная плашка направления и номинал; названия,
    // подписи, «осталось» и записи нейтральны, закрытый долг нейтрален целиком.
    val directionColor = if (loan.op.kind == DebtOpKind.LEND) incomeColor else expenseColor
    val overdueDays = (loan.dueStatus as? DebtDueStatus.Open)?.overdueDays ?: 0
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "debts_card_chevron",
    )
    // Состояние раскрытия озвучено явно: тап карточки — цель раскрытия.
    val expandedStateText = stringResource(
        if (expanded) R.string.debts_flat_state_expanded else R.string.debts_flat_state_collapsed,
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            // Раскрытие и свёртывание анимируют высоту: свайп-контейнер
            // и сам список следуют за фактическим размером карточки.
            .animateContentSize()
            .clip(DebtStyle.cardShape)
            .combinedClickable(
                onClick = onToggleExpand,
                onLongClick = onOpenLoanSheet,
                onLongClickLabel = editActionLabel,
                role = Role.Button,
            )
            .semantics { stateDescription = expandedStateText }
            .then(
                if (repayActionLabel != null && onSwipeRepay != null) {
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(repayActionLabel) {
                                onSwipeRepay()
                                true
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
        shape = DebtStyle.cardShape,
        // Тональная карточка без рамки: глубина цветом поверхности.
        // Закрытая — на самой низкой поверхности: приглушена без альфы
        // поверх текста, все цвета текста — явные роли схемы с контрастом
        // не ниже 4.5:1.
        colors = CardDefaults.cardColors(
            containerColor = if (group.isSettled) {
                MaterialTheme.colorScheme.surfaceContainerLowest
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(DebtStyle.inset)) {
            // Шапка: тональная плашка направления ведущей, название и
            // подзаголовок; номинал справа, за ним хвостовой шеврон.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(DirectionBadgeSize)
                        // Тональная плашка в цвете стороны долга: та же
                        // 18% заливка под тем же цветом глифа, что у 40dp
                        // DebtIcon строк. Закрытый долг нейтрален целиком.
                        .background(
                            if (group.isSettled) {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            } else {
                                directionColor.copy(alpha = 0.18f)
                            },
                            DebtStyle.pill,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = debtDirectionIcon(loan.op.kind),
                        contentDescription = null,
                        tint = if (group.isSettled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            directionColor
                        },
                        modifier = Modifier.size(DirectionIconSize),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = DebtStyle.gap, end = DebtStyle.gap),
                ) {
                    Text(
                        text = stringResource(debtKindLabelRes(loan.op.kind)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (group.isSettled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        // Компактная дата на каждой карточке ([debtCompactDateTime]):
                        // время у сегодняшней, короткая дата в текущем году,
                        // с годом в предыдущем.
                        Text(
                            text = debtCompactDateTime(loan.op.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (overdueDays > 0) {
                            // Просрочка — нейтральные метаданные: цвет ошибки
                            // зарезервирован за диалогами подтверждения.
                            Text(
                                text = pluralStringResource(
                                    R.plurals.counterparty_overdue_days,
                                    overdueDays,
                                    overdueDays,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = DebtStyle.gap),
                            )
                        }
                    }
                }
                // Номинал в цвете позиции долга: зелёная «должны мне» у
                // выдачи, красная «должен я» у займа; у закрытого долга —
                // приглушённый onSurfaceVariant.
                Text(
                    text = debtAmount(group.principalMinor, currency),
                    style = DebtStyle.amount,
                    color = if (group.isSettled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        directionColor
                    },
                )
                // Хвостовой шеврон раскрытия: 48dp тач-цель без собственного
                // действия — вся карточка тапается; поворот анимирован.
                Box(
                    modifier = Modifier.size(ChevronTarget),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(ChevronIconSize)
                            .rotate(chevronRotation),
                    )
                }
            }
            // Прогресс с суммой остатка: только у активного долга, уже
            // получившего погашение — нулевой оплате блока нет, номинал
            // уже назван шапкой. Полоса — первичным цветом; остаток —
            // одним нейтральным «осталось» без цвета стороны; списанная
            // доля названа отдельно и погашением не считается.
            if (!group.isSettled) {
                val repaidMinor = group.entries
                    .filter { entry -> entry.row.op.kind in repaymentKinds }
                    .sumOf { entry -> entry.allocatedMinor }
                val writeOffMinor = group.entries
                    .filter { entry -> entry.row.op.kind == DebtOpKind.WRITE_OFF }
                    .sumOf { entry -> entry.allocatedMinor }
                if (repaidMinor > 0L) {
                    Column(
                        modifier = Modifier.padding(start = HeaderTitleIndent, top = DebtStyle.gap),
                    ) {
                        DebtProgressBar(
                            fraction = group.progress,
                            fill = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(
                                R.string.debts_op_remaining,
                                debtAmount(group.outstandingMinor, currency),
                            ),
                            style = MaterialTheme.typography.bodySmall
                                .copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (writeOffMinor > 0L) {
                            Text(
                                text = stringResource(
                                    R.string.debts_group_write_off,
                                    debtAmount(writeOffMinor, currency),
                                ),
                                style = MaterialTheme.typography.bodySmall
                                    .copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
            if (expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = DebtStyle.gap)) {
                    (loan.dueStatus as? DebtDueStatus.Closed)?.let { closed ->
                        // Дни закрытия от срока: раньше — плюсом в подписи,
                        // позже — с той же разницей; срок не задан — строки нет.
                        Text(
                            text = debtClosedTimingText(closed.daysDelta),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            // По главному столбцу шапки: название и запись сходятся.
                            modifier = Modifier.padding(start = HeaderTitleIndent, bottom = 6.dp),
                        )
                    }
                    // Компактные строки записей с втяжкой второго уровня:
                    // время, короткая подпись, сумма; доли платежа и действия
                    // переезжали в шторку деталей по тапу строки.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = DebtStyle.inset),
                    ) {
                        group.entries.forEach { entry ->
                            DebtCardEntryRow(
                                entry = entry,
                                currencySymbols = currencySymbols,
                                onOpenSheet = { onOpenEntrySheet(entry.row.op.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Компактная строка записи внутри раскрытой карточки: только время
 * ([debtClockTime]), короткая подпись вида записи и номинал всей записи
 * справа без знака. Только время: полную дату со временем печатает
 * шторка деталей по тапу строки, а подпись строки переносится,
 * не усекается. Дробная доля записи в долг и действия редактирования
 * переезжали в шторку деталей; тач-цель не уже 48dp.
 */
@Composable
private fun DebtCardEntryRow(
    entry: DebtLoanEntry,
    currencySymbols: Map<String, String>,
    onOpenSheet: () -> Unit,
) {
    val op = entry.row.op
    val symbol = debtCurrencyMarker(op.currencyCode, currencySymbols)
    val timeText = debtClockTime(op.date)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onOpenSheet)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(debtEntryShortLabelRes(op.kind)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(start = DebtStyle.gap, end = DebtStyle.gap),
        )
        Text(
            text = debtAmount(abs(op.deltaMinor), symbol),
            style = DebtStyle.amount,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Шторка деталей записи карточки: полная дата со временем, номинал всей
 * записи и доля платежа в этот долг — общее сведение платежа между долгами
 * названо здесь, а не на карте; доля печатается, только когда платёж делится
 * между разными долгами: целиком ушедший в этот долг платёж не дублирует
 * сумму выше. Ровно два нейтральных действия: «Править»
 * и, у денежного погашения, «Отменить погашение» переходом к существующему
 * подтверждению удаления, где делившийся между долгами платёж назван
 * целиком. Ссылка выключена, пока показан снекбар отмены ([actionsEnabled]).
 */
@Composable
private fun DebtEntrySheetBody(
    entry: DebtLoanEntry,
    currencySymbols: Map<String, String>,
    actionsEnabled: Boolean,
    onEditClick: () -> Unit,
    onCancelRepaymentClick: () -> Unit,
) {
    val op = entry.row.op
    val zone = ZoneId.systemDefault()
    val symbol = debtCurrencyMarker(op.currencyCode, currencySymbols)
    Text(
        text = stringResource(debtKindLabelRes(op.kind)),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(
            R.string.debts_compact_entry_date_time,
            LocalizedDates.mediumDate(Instant.ofEpochMilli(op.date).atZone(zone).toLocalDate()),
            LocalizedDates.time(op.date, zone),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = debtAmount(abs(op.deltaMinor), symbol),
        style = DebtStyle.amount,
        color = MaterialTheme.colorScheme.onSurface,
    )
    // Доля записи в этот долг: единственное место на экране с этим сведением.
    // Скрывается, если платёж целиком в этом долге: тогда доля совпадает
    // с номиналом выше и строка была бы дубликатом.
    if (entry.allocatedMinor != abs(op.deltaMinor)) {
        Text(
            text = stringResource(
                debtEntryShareLabelRes(op.kind),
                debtAmount(entry.allocatedMinor, symbol),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextButton(
            onClick = onEditClick,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Text(stringResource(R.string.common_edit))
        }
        if (op.kind in repaymentKinds) {
            // Отмена идёт по существующему маршруту правки этой записи
            // с одноразовым флагом: подтверждение удаления открыто сразу,
            // сумма и весь его раздел (доли в другие долги тоже) названы
            // в диалоге. Цвет кнопок нейтральный: решение за подтверждением.
            TextButton(
                enabled = actionsEnabled,
                onClick = onCancelRepaymentClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text(stringResource(R.string.debts_flat_sheet_cancel_repayment))
            }
        }
    }
}

/**
 * Шторка деталей долга: полная дата со временем, номинал в цвете позиции
 * долга — выдача зелёная «должны мне», заём красная «должен я», у закрытого
 * долга приглушённый onSurfaceVariant — дни закрытия от срока — раньше,
 * вовремя, позже — и срок возврата, если задан. Единственное действие —
 * нейтральное «Править» существующей формой долга: долгое нажатие карточки —
 * обычный вход сюда.
 */
@Composable
private fun DebtLoanSheetBody(
    group: DebtLoanGroup,
    currencySymbols: Map<String, String>,
    incomeColor: Color,
    expenseColor: Color,
    onEditClick: () -> Unit,
) {
    val loan = group.loan
    val zone = ZoneId.systemDefault()
    val symbol = debtCurrencyMarker(loan.op.currencyCode, currencySymbols)
    Text(
        text = stringResource(debtKindLabelRes(loan.op.kind)),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(
            R.string.debts_compact_entry_date_time,
            LocalizedDates.mediumDate(Instant.ofEpochMilli(loan.op.date).atZone(zone).toLocalDate()),
            LocalizedDates.time(loan.op.date, zone),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // Тот же номинал, что на карте: цвет позиции долга, у закрытого
    // долга — приглушённый onSurfaceVariant.
    Text(
        text = debtAmount(group.principalMinor, symbol),
        style = DebtStyle.amount,
        color = if (group.isSettled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            if (loan.op.kind == DebtOpKind.LEND) incomeColor else expenseColor
        },
    )
    (loan.dueStatus as? DebtDueStatus.Closed)?.let { closed ->
        Text(
            text = debtClosedTimingText(closed.daysDelta),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    loan.op.dueDate?.let { due ->
        Text(
            text = stringResource(
                R.string.debts_due_label,
                LocalizedDates.mediumDate(Instant.ofEpochMilli(due).atZone(zone).toLocalDate()),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextButton(
            onClick = onEditClick,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Text(stringResource(R.string.common_edit))
        }
    }
}

/** Обёртка шторки деталей: модальный низ с нейтральной поверхностью. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtDetailsSheet(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DebtStyle.inset)
                .padding(bottom = DebtStyle.inset),
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            content()
        }
    }
}

/**
 * Единая шапка статусной секции: «Активные (N)», «Нераспределённые (N)»,
 * «Закрытые (N)» — одним начертанием, без подложки, flush с краем карточек
 * по экранному отступу 16dp. [expanded] задан только секции-переключателю:
 * шеврон хвостом — декоративный глиф, состояние раскрытия озвучено
 * существующими строками раскрытия; тап по всей шапке сворачивает и
 * разворачивает секцию.
 */
@Composable
private fun DebtSectionHeader(
    @StringRes labelRes: Int,
    count: Int,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
) {
    val stateText: String? = when (expanded) {
        true -> stringResource(R.string.debts_flat_state_expanded)
        false -> stringResource(R.string.debts_flat_state_collapsed)
        null -> null
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onToggle != null) {
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        // Тап по шапке целиком: тач-цель не уже 48dp.
                        .clickable(
                            onClick = onToggle,
                            role = Role.Button,
                        )
                } else {
                    Modifier
                },
            )
            .semantics {
                stateText?.let { stateDescription = it }
            }
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = stringResource(labelRes, count),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (expanded != null) {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = DebtStyle.gap),
            )
        }
    }
}

/**
 * Простая скруглённая полоса прогресса долга: без зазора и точки на хвосте —
 * сплошная дорожка с заполнением позиции долга первичным цветом. Дорожка —
 * самый глубокий тональный цвет контейнера: контраст с картой и заполнением
 * достаточный. Диапазон озвучен атрибутом прогресса: TalkBack читает процент.
 */
@Composable
private fun DebtProgressBar(
    fraction: Float,
    fill: Color,
    modifier: Modifier = Modifier,
) {
    val value = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(ProgressHeight)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(value)
                .clip(RoundedCornerShape(percent = 50))
                .background(fill),
        )
    }
}

/** Нейтральная стрелка направления долга в шапке: выдан — вверх, взят — вниз. */
private fun debtDirectionIcon(kind: DebtOpKind): ImageVector = when (kind) {
    DebtOpKind.BORROW -> Icons.Filled.ArrowDownward
    else -> Icons.Filled.ArrowUpward
}

/**
 * Знак валюты сумм карточек: словарь символов экрана плюс общее правило
 * долговых экранов — редкий глиф VND печатается ISO-кодом
 * ([debtDisplaySymbol]); нет символа в словаре — код. Общая с карточками
 * излишков ([UnallocatedDebtCard]).
 */
internal fun debtCurrencyMarker(currencyCode: String, symbols: Map<String, String>): String =
    debtDisplaySymbol(currencyCode, symbols[currencyCode] ?: currencyCode)

/** Короткая подпись вида записи: у денежного погашения — «Получено»/«Отправлено». */
@StringRes
private fun debtEntryShortLabelRes(kind: DebtOpKind): Int = when (kind) {
    DebtOpKind.REPAY_IN -> R.string.debts_flat_entry_received
    DebtOpKind.REPAY_OUT -> R.string.debts_flat_entry_sent
    DebtOpKind.WRITE_OFF -> R.string.debts_kind_write_off
    else -> debtKindLabelRes(kind)
}

/** Подпись доли записи: у списания — «Списано», у погашения — «В счёт долга». */
@StringRes
private fun debtEntryShareLabelRes(kind: DebtOpKind): Int = if (kind == DebtOpKind.WRITE_OFF) {
    R.string.debts_group_write_off
} else {
    R.string.debts_group_allocated_share
}

/** Дни закрытия долга от срока: вовремя, раньше — плюсом словом, позже — разницей. */
@Composable
private fun debtClosedTimingText(daysDelta: Int): String {
    val days = abs(daysDelta)
    return when {
        daysDelta == 0 -> stringResource(R.string.counterparty_closed_on_time)
        daysDelta < 0 -> pluralStringResource(
            R.plurals.counterparty_closed_early,
            days,
            days,
        )
        else -> pluralStringResource(
            R.plurals.counterparty_closed_late,
            days,
            days,
        )
    }
}

/**
 * Страж горизонтальных жестов у несвайпных карточек: длинное перетаскивание
 * доезжало до click-цели и срабатывало по отпускании пальца. No-op draggable
 * съедает перетаскивание после спуска по горизонтали (за тач-слоп); тапы,
 * долгие нажатия — до спуска ничего не съедено — и вертикальный скролл
 * списка не задеты.
 */
@Composable
internal fun Modifier.horizontalDragGuard(): Modifier = draggable(
    orientation = Orientation.Horizontal,
    state = rememberDraggableState { },
)
