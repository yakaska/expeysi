package com.expeysi.app.ui.debts

import com.expeysi.app.R
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.Currency
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.domain.ProfitAndLoss
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** Строка списка долгов: контрагент и его остатки по валютам. */
data class DebtsRow(
    val counterparty: CounterpartyEntity,
    /** Остатки «контрагент × валюта», отсортированы по модулю по убыванию. */
    val balances: List<DebtCalculator.Balance>,
    /**
     * У контрагента просроченный срок: долг с датой возврата раньше сегодня,
     * чья пара «контрагент × валюта» ещё не закрыта (см. [overdueCounterpartyIds]).
     */
    val overdueDays: Int? = null,
    val overdue: Boolean = overdueDays != null,
)

/** Сортировка строк списка долгов; по умолчанию — по имени, как в БД. */
enum class DebtsSort {
    NAME,

    /** По наибольшему модулю остатка (в любой валюте). */
    BALANCE,

    /** Сначала просроченные, дальше по модулю остатка. */
    OVERDUE,
}

/** Фильтр строки по стороне долга: все, «должны мне», «должен я». */
enum class DebtsSideFilter {
    ALL,
    OWED_TO_ME,
    OWED_BY_ME,
}

/** Сводка всех долгов: по каждой валюте суммарно на каждой стороне. */
data class DebtsTotals(
    /** Контрагенты должны: сумма положительных остатков. */
    val owedToMe: Map<String, Long>,
    /** Должен я: сумма модулей отрицательных остатков. */
    val owedByMe: Map<String, Long>,
    /** Последняя долговая операция по валюте: задаёт порядок строк сводки. */
    val latestOperationAt: Map<String, Long> = emptyMap(),
)

/**
 * Коды валют для таблицы сводки с учётом фильтра стороны: валюта по умолчанию
 * идёт первой, остальные — по дате последней операции (свежие выше), затем по
 * коду. Валюты, пустые в выбранной стороне, не попадают в список.
 */
fun summaryCurrencyCodes(totals: DebtsTotals, side: DebtsSideFilter): List<String> {
    val codes = when (side) {
        DebtsSideFilter.ALL -> totals.owedToMe.keys + totals.owedByMe.keys
        DebtsSideFilter.OWED_TO_ME -> totals.owedToMe.keys
        DebtsSideFilter.OWED_BY_ME -> totals.owedByMe.keys
    }
    return codes.distinct().sortedWith(
        compareByDescending<String> { it == Currency.DEFAULT }
            .thenByDescending { totals.latestOperationAt[it] ?: Long.MIN_VALUE }
            .thenBy { it },
    )
}

/**
 * Итоги по всем контрагентам, включая архивных и закрытых: секция скрывает
 * строку, но не отменяет сам долг — сводка показывает его целиком.
 */
fun debtsTotals(rows: List<DebtsRow>): DebtsTotals = DebtsTotals(
    owedToMe = rows
        .asSequence()
        .flatMap { it.balances }
        .filter { it.balanceMinor > 0 }
        .groupBy { it.currencyCode }
        .mapValues { (_, list) -> list.sumOf { it.balanceMinor } },
    owedByMe = rows
        .asSequence()
        .flatMap { it.balances }
        .filter { it.balanceMinor < 0 }
        .groupBy { it.currencyCode }
        .mapValues { (_, list) -> list.sumOf { abs(it.balanceMinor) } },
)

/**
 * Порядок строк выбранной сортировки. NAME — по алфавиту без регистра;
 * BALANCE — по наибольшему модулю остатка строки, запасной ключ — имя;
 * OVERDUE — просроченные первыми, дальше по модулю остатка.
 */
fun sortDebtsRows(rows: List<DebtsRow>, sort: DebtsSort): List<DebtsRow> = when (sort) {
    DebtsSort.NAME -> rows.sortedBy { it.counterparty.name.lowercase() }
    DebtsSort.BALANCE -> rows.sortedWith(
        compareByDescending<DebtsRow> { maxBalanceMagnitude(it) }
            .thenBy { it.counterparty.name.lowercase() },
    )
    DebtsSort.OVERDUE -> rows.sortedWith(
        compareByDescending<DebtsRow> { it.overdue }
            .thenByDescending { maxBalanceMagnitude(it) }
            .thenBy { it.counterparty.name.lowercase() },
    )
}

/** Наибольший модуль остатка строки: «сколько весит» этот контрагент. */
private fun maxBalanceMagnitude(row: DebtsRow): Long = row.balances
    .maxOfOrNull { abs(it.balanceMinor) } ?: 0L

private fun DebtsRow.matches(side: DebtsSideFilter): Boolean = when (side) {
    DebtsSideFilter.ALL -> true
    DebtsSideFilter.OWED_TO_ME -> balances.any { it.balanceMinor > 0L }
    DebtsSideFilter.OWED_BY_ME -> balances.any { it.balanceMinor < 0L }
}

fun filterDebtsRows(rows: List<DebtsRow>, side: DebtsSideFilter): List<DebtsRow> = if (side == DebtsSideFilter.ALL) rows else rows.filter { it.matches(side) }

/**
 * Идентификаторы контрагентов с просроченным сроком: долг с датой возврата
 * раньше начала сегодняшнего дня ([DebtCalculator.isOverdue]), у которого
 * пара «контрагент × валюта» ещё не закрыта. Сравнение идёт в валюте
 * операции — резолвер получает код по id счёта.
 *
 * TODO: напоминания о приближающихся сроках (как у расходного напоминания)
 * сознательно не построены — это отдельный воркер и настройка; вернуться при
 * явном запросе.
 */
fun overdueCounterpartyIds(
    transactions: List<TransactionEntity>,
    balances: List<DebtCalculator.Balance>,
    todayStartMillis: Long,
    currencyCodeOfAccount: (String) -> String,
): Set<String> = overdueDates(transactions, balances, todayStartMillis, currencyCodeOfAccount).keys

internal fun overdueDates(
    transactions: List<TransactionEntity>,
    balances: List<DebtCalculator.Balance>,
    todayStartMillis: Long,
    currencyCodeOfAccount: (String) -> String,
    adjustments: List<DebtAdjustmentEntity> = emptyList(),
): Map<String, Long> {
    val openPairs = balances
        .filter { it.balanceMinor != 0L }
        .map { it.counterpartyId to it.currencyCode }
        .toSet()
    val histories = mutableMapOf<Pair<String, String>, MutableList<DebtOp>>()
    for (tx in transactions) {
        if (tx.deleted || tx.counterpartyId.isEmpty()) continue
        val pair = tx.counterpartyId to currencyCodeOfAccount(tx.accountId)
        if (pair !in openPairs) continue
        val op = CounterpartyDebtHistory.transactionOp(tx, pair.second) ?: continue
        histories.getOrPut(pair) { mutableListOf() }.add(op)
    }
    for (adjustment in adjustments) {
        if (adjustment.deleted) continue
        val pair = adjustment.counterpartyId to adjustment.currencyCode
        histories[pair]?.add(CounterpartyDebtHistory.adjustmentOp(adjustment))
    }
    val dates = mutableMapOf<String, Long>()
    for ((pair, ops) in histories) {
        if (ops.none { it.dueDate != null }) continue
        var balance = 0L
        var earliest: Long? = null
        // Порядок совпадает с историей контрагента, включая операции в одну миллисекунду.
        ops.sortWith(compareBy({ it.date }, { it.updatedAt }, { it.id }))
        for (op in ops) {
            val before = balance
            balance += op.deltaMinor
            if (balance == 0L || DebtCalculator.flipsSign(before, balance)) earliest = null
            val due = op.dueDate ?: continue
            if (op.kind != DebtOpKind.LEND && op.kind != DebtOpKind.BORROW) continue
            if (balance == 0L || (balance > 0L) != (op.deltaMinor > 0L)) continue
            if (DebtCalculator.isOverdue(due, todayStartMillis) && (earliest == null || due < earliest)) {
                earliest = due
            }
        }
        val due = earliest ?: continue
        dates[pair.first] = minOf(dates[pair.first] ?: due, due)
    }
    return dates
}

/** «Все» включает и контрагентов без долгов. Смешанные долги учитываются в обоих направлениях. */
data class DebtsSideCounts(
    val all: Int = 0,
    val owedToMe: Int = 0,
    val owedByMe: Int = 0,
)

data class DebtsUiState(
    val rows: List<DebtsRow>,
    val archived: List<DebtsRow>,
    val totals: DebtsTotals,
    val currencySymbols: Map<String, String>,
    /** Неархивные строки по сторонам, до фильтра: подписи сегментов и пустые состояния. */
    val sideCounts: DebtsSideCounts = DebtsSideCounts(),
    /** Фильтр строк по стороне долга: применён к неархивным строкам. */
    val sideFilter: DebtsSideFilter = DebtsSideFilter.ALL,
    /** Выбранная сортировка строк. */
    val sort: DebtsSort = DebtsSort.NAME,
)

internal fun debtsUiState(
    rows: List<DebtsRow>,
    currencySymbols: Map<String, String>,
    sort: DebtsSort,
    sideFilter: DebtsSideFilter,
    latestOperationAt: Map<String, Long> = emptyMap(),
): DebtsUiState {
    val (archived, active) = rows.partition { it.counterparty.archived }
    return DebtsUiState(
        rows = sortDebtsRows(filterDebtsRows(active, sideFilter), sort),
        archived = sortDebtsRows(archived, sort),
        totals = debtsTotals(rows).copy(latestOperationAt = latestOperationAt),
        currencySymbols = currencySymbols,
        sideCounts = DebtsSideCounts(
            all = active.size,
            owedToMe = active.count { it.matches(DebtsSideFilter.OWED_TO_ME) },
            owedByMe = active.count { it.matches(DebtsSideFilter.OWED_BY_ME) },
        ),
        sideFilter = sideFilter,
        sort = sort,
    )
}

/* ----------------------- Отображение остатков строки ----------------------- */

/** Открытые остатки контакта по направлениям: нулевые пары сюда не входят. */
data class DebtsRowDirections(
    /** Контрагент должен по валютам: положительные остатки. */
    val owedToMe: List<DebtCalculator.Balance>,
    /** Я должен по валютам: отрицательные остатки. */
    val owedByMe: List<DebtCalculator.Balance>,
) {
    val isEmpty: Boolean get() = owedToMe.isEmpty() && owedByMe.isEmpty()
}

/** Делит остатки строки на «мне должны» и «я должен», сохраняя их порядок. */
fun debtsRowDirections(balances: List<DebtCalculator.Balance>): DebtsRowDirections {
    val open = balances.filter { it.balanceMinor != 0L }
    return DebtsRowDirections(
        owedToMe = open.filter { it.balanceMinor > 0L },
        owedByMe = open.filter { it.balanceMinor < 0L },
    )
}

/** Тон строки долга: зелёный — должны мне, красный — должен я, серый — закрыт. */
enum class DebtsTone { POSITIVE, NEGATIVE, NEUTRAL }

/** Как показать строку контрагента: тон цвета сумм и признак закрытого остатка. */
data class DebtsRowDisplay(
    val tone: DebtsTone,
    val nonZeroBalances: List<DebtCalculator.Balance>,
) {
    val settled: Boolean get() = nonZeroBalances.isEmpty()
}

/**
 * Отображение строки по знаковым остаткам: тон — по направлению. Зелёный —
 * контрагент должен в какой-то валюте, красный — должен он; смешанные
 * направления — нейтральный серый, нулевые остатки скрывают свои суммы.
 */
fun debtsRowDisplay(balances: List<DebtCalculator.Balance>): DebtsRowDisplay {
    val nonZero = balances.filter { it.balanceMinor != 0L }
    val owesYou = nonZero.any { it.balanceMinor > 0L }
    val owedByYou = nonZero.any { it.balanceMinor < 0L }
    val tone = when {
        owesYou && !owedByYou -> DebtsTone.POSITIVE
        !owesYou && owedByYou -> DebtsTone.NEGATIVE
        else -> DebtsTone.NEUTRAL
    }
    return DebtsRowDisplay(
        tone = tone,
        nonZeroBalances = nonZero,
    )
}

/** Инициалы для аватара: первые буквы первых двух слов, верхним регистром. */
fun counterpartyInitials(name: String): String = name
    .trim()
    .split(Regex("\\s+"))
    .mapNotNull { word -> word.firstOrNull(Char::isLetterOrDigit)?.uppercase() }
    .take(2)
    .joinToString("")

/**
 * Ключ результата «создан контрагент» на savedStateHandle записи формы
 * долговой операции: экран создания пишет id, форма — подставляет его.
 */
const val DEBTS_PICKED_COUNTERPARTY_ID = "picked_counterparty_id"

/**
 * Подпись типа долговой операции для лент: «Долг выдан», «Погашение
 * получено»… null — тип не долговая операция, подписи у него нет.
 */
fun debtKindLabelRes(type: TxType): Int? = when (type) {
    TxType.DEBT_LEND -> R.string.debts_kind_lend
    TxType.DEBT_BORROW -> R.string.debts_kind_borrow
    TxType.DEBT_REPAY_IN -> R.string.debts_kind_repay_in
    TxType.DEBT_REPAY_OUT -> R.string.debts_kind_repay_out
    else -> null
}

/**
 * Направление денег в форме долговой операции: «отдаю» — деньги уходят
 * со счёта контрагенту, «получаю» — приходят от него. Хранится wire-строкой
 * в аргументах маршрута.
 */
enum class DebtDirection(val wire: String) {
    OUT("out"),
    IN("in"),
    ;

    companion object {
        fun fromWire(value: String?): DebtDirection = if (value == IN.wire) IN else OUT
    }
}

/** Валюта счёта — валюта его баланса; без баланса — валюта самого счёта. */
fun currencyCodeOfAccount(account: AccountEntity, balances: Map<String, BalanceEntity>): String = balances[account.balanceId]?.currencyCode ?: account.currencyCode

/* ------------------------- Сводные данные по долгам ------------------------- */

/** Род события долга: поток операции или корректировка. */
enum class DebtEventKind { LEND, BORROW, REPAY_IN, REPAY_OUT, OPENING_BALANCE, WRITE_OFF }

/**
 * Событие долга для периодных расчётов: знаковый вклад в остаток пары
 * «контрагент × валюта» в момент [dateMillis] (epoch millis, локальная
 * дата автора). Знак совпадает с дельтой [DebtCalculator]: плюс — деньги
 * на счёт при положительном остатке, минус — уменьшают его.
 */
data class DebtEvent(
    val counterpartyId: String,
    val currencyCode: String,
    val dateMillis: Long,
    val deltaMinor: Long,
    val kind: DebtEventKind,
)

/** Сводный вклад долгов на текущий момент: дельты операций и дней просрочки. */
data class DebtLedgerData(
    val deltas: List<DebtCalculator.Delta>,
    /**
     * Те же вклады с датами и родом: периодная аналитика (баланс на момент,
     * потоки по бакетам) фильтрует и складывает события по времени.
     */
    val events: List<DebtEvent>,
    /** Дней просрочки по id контрагента: есть только у открытых сроков. */
    val overdueDays: Map<String, Int>,
)

/**
 * Вклады всех долговых операций и корректировок в остатки. Валюта
 * операции резолвится по счёту, корректировка несёт валюту сама; здесь
 * же считаются идентификаторы просроченных контрагентов — даты возврата
 * живут на долговых операциях. Дельты выводятся из [DebtEvent], чтобы
 * знаковое правило существовало в одном месте ([DebtCalculator.transactionDelta]).
 */
fun debtLedgerData(
    transactions: List<TransactionEntity>,
    adjustments: List<DebtAdjustmentEntity>,
    accounts: List<AccountEntity>,
    balances: List<BalanceEntity>,
    zone: ZoneId,
): DebtLedgerData {
    val balancesById = balances.associateBy { it.id }
    val currencyByAccount = accounts.associate { it.id to currencyCodeOfAccount(it, balancesById) }
    val transactionEvents = transactions
        .filterNot { it.deleted }
        .mapNotNull { transaction ->
            val type = TxType.fromWire(transaction.type)
            val delta = DebtCalculator.transactionDelta(type, transaction.amountMinor)
                ?: return@mapNotNull null
            val counterpartyId = transaction.counterpartyId
            if (counterpartyId.isEmpty()) {
                return@mapNotNull null
            }
            val kind = when (type) {
                TxType.DEBT_LEND -> DebtEventKind.LEND
                TxType.DEBT_BORROW -> DebtEventKind.BORROW
                TxType.DEBT_REPAY_IN -> DebtEventKind.REPAY_IN
                else -> DebtEventKind.REPAY_OUT
            }
            DebtEvent(
                counterpartyId = counterpartyId,
                currencyCode = currencyByAccount[transaction.accountId].orEmpty(),
                dateMillis = transaction.date,
                deltaMinor = delta,
                kind = kind,
            )
        }
    val adjustmentEvents = adjustments
        .filterNot { it.deleted }
        .map { adjustment ->
            DebtEvent(
                counterpartyId = adjustment.counterpartyId,
                currencyCode = adjustment.currencyCode,
                dateMillis = adjustment.date,
                deltaMinor = adjustment.amountMinor,
                kind = when (DebtAdjustmentKind.fromWire(adjustment.kind)) {
                    DebtAdjustmentKind.OPENING_BALANCE -> DebtEventKind.OPENING_BALANCE
                    DebtAdjustmentKind.WRITE_OFF -> DebtEventKind.WRITE_OFF
                },
            )
        }
    val events = transactionEvents + adjustmentEvents
    val deltas = events.map { DebtCalculator.Delta(it.counterpartyId, it.currencyCode, it.deltaMinor) }
    val todayStart = ProfitAndLoss.todayStartMillis(zone)
    val today = Instant.ofEpochMilli(todayStart).atZone(zone).toLocalDate()
    return DebtLedgerData(
        deltas = deltas,
        events = events,
        overdueDays = overdueDates(
            transactions = transactions,
            adjustments = adjustments,
            balances = DebtCalculator.balances(deltas),
            todayStartMillis = todayStart,
            currencyCodeOfAccount = { accountId -> currencyByAccount[accountId].orEmpty() },
        ).mapValues { (_, dueMillis) ->
            val due = Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
            CounterpartyDebtHistory.closedDaysDelta(today, due)
        },
    )
}

/**
 * Последняя долговая операция по каждой валюте среди операций перечисленных
 * контрагентов: по ней сводка сортирует валютные строки. Удалённых
 * контрагентов в [counterpartyIds] нет; операции без валюты не учитываются.
 */
fun latestOperationAtByCurrency(
    events: List<DebtEvent>,
    counterpartyIds: Set<String>,
): Map<String, Long> = events
    .asSequence()
    .filter { it.counterpartyId in counterpartyIds && it.currencyCode.isNotEmpty() }
    .groupBy { it.currencyCode }
    .mapValues { (_, currencyEvents) -> currencyEvents.maxOf { it.dateMillis } }

/**
 * Строки списка долгов по контрагентам: остатки по валютам — по модулю
 * по убыванию, просрочки приписаны по id. Удалённые контрагенты скрыты,
 * архивные остаются.
 */
fun debtsRows(
    counterparties: List<CounterpartyEntity>,
    deltas: List<DebtCalculator.Delta>,
    overdueDays: Map<String, Int>,
): List<DebtsRow> {
    val balancesByCounterparty = DebtCalculator.balances(deltas).groupBy { it.counterpartyId }
    return counterparties
        .filterNot { it.deleted }
        .map { counterparty ->
            DebtsRow(
                counterparty = counterparty,
                balances = balancesByCounterparty[counterparty.id].orEmpty()
                    .sortedByDescending { abs(it.balanceMinor) },
                overdueDays = overdueDays[counterparty.id],
            )
        }
}
